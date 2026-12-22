package com.profpay.core.database.entities.wallet

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "balance_refresh", indices = [Index(value = ["owner", "address", "token"], unique = true)])
data class BalanceRefresh(
    val owner: String,
    val address: String,
    val token: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "0") val retryAt: Long = 0,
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
data class ShownNotification(
    @PrimaryKey val eventId: String,
    @Embedded(prefix = "transfer_") val transfer: NotificationTransferHint? = null,
    val pendingDeliveryId: String? = null,
)

data class NotificationTransferHint(
    @ColumnInfo(name = "wallet_id") val walletId: Long? = null,
    @ColumnInfo(name = "sender") val sender: String? = null,
    @ColumnInfo(name = "recipient") val recipient: String? = null,
    @ColumnInfo(name = "token") val token: String? = null,
    @ColumnInfo(name = "amount") val amount: String? = null,
)

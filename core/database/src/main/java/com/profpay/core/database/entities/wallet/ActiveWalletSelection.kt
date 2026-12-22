package com.profpay.core.database.entities.wallet

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "active_wallet",
    foreignKeys = [
        ForeignKey(
            entity = WalletProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["wallet_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("wallet_id")],
)
data class ActiveWalletSelection(
    @ColumnInfo(name = "wallet_id") val walletId: Long?,
    @PrimaryKey val id: Int = 0,
)

package com.profpay.core.database.entities.wallet

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "automatic_aml_jobs",
    foreignKeys = [
        ForeignKey(
            entity = WalletProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["walletId", "createdAt"])],
)
data class AutomaticAmlJob(
    @PrimaryKey val txId: String,
    val walletId: Long,
    val userId: Long,
    val address: String,
    val token: String,
    val createdAt: Long,
    val submissionStarted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val retryAt: Long = 0,
)

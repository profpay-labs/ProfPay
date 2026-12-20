package com.profpay.core.database.entities.wallet

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "address_activations")
data class AddressActivation(
    @PrimaryKey val payer: String,
    val recipient: String,
    val txId: String,
    val expiresAt: Long,
    val cost: String,
)

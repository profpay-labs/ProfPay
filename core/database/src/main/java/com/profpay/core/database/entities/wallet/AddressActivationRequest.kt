package com.profpay.core.database.entities.wallet

import androidx.room.Entity

@Entity(tableName = "address_activation_requests", primaryKeys = ["payer", "recipient"])
data class AddressActivationRequest(val payer: String, val recipient: String)

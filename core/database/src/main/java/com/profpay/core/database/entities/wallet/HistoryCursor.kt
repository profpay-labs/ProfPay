package com.profpay.core.database.entities.wallet

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history_cursors")
data class HistoryCursor(@PrimaryKey val address: String, val position: Long)

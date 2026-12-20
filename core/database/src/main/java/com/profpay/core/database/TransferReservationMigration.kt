package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val TRANSFER_RESERVATION_MIGRATION = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transfer_attempts ADD COLUMN canonicalId TEXT")
        db.execSQL("ALTER TABLE transfer_attempts ADD COLUMN sourceTransactionId INTEGER")
        db.execSQL("ALTER TABLE transfer_attempts ADD COLUMN commissionPayer TEXT")
        db.execSQL("ALTER TABLE transfer_attempts ADD COLUMN reservedCommission TEXT")
        db.execSQL(
            """
            CREATE TABLE address_activation_requests (
                payer TEXT NOT NULL, recipient TEXT NOT NULL, PRIMARY KEY (payer, recipient)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE address_activations (
                payer TEXT NOT NULL PRIMARY KEY, recipient TEXT NOT NULL, txId TEXT NOT NULL,
                expiresAt INTEGER NOT NULL, cost TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }
}

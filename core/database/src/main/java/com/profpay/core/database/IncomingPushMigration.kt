package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val INCOMING_PUSH_MIGRATION = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE incoming_push (
                txId TEXT NOT NULL, eventKey TEXT NOT NULL, sender TEXT NOT NULL, recipient TEXT NOT NULL,
                token TEXT NOT NULL, amount TEXT NOT NULL, blockTimestamp INTEGER NOT NULL,
                walletId INTEGER NOT NULL, appId TEXT, allowPayments INTEGER NOT NULL,
                receivedAt INTEGER NOT NULL, retryAt INTEGER NOT NULL, verifiedKey TEXT,
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE UNIQUE INDEX index_incoming_push_claim
                ON incoming_push (txId, eventKey, sender, recipient, token, amount, blockTimestamp, walletId)
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX index_incoming_push_retryAt_id ON incoming_push (retryAt, id)")
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN pendingDeliveryId TEXT")
    }
}

package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Старые записи получат точный ключ события при первой сверке с сервером.
val HISTORY_MIGRATION = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN event_key TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN incoming_claimed INTEGER NOT NULL DEFAULT 0")
        // Повторная доставка старого push не должна запускать платные действия после обновления.
        db.execSQL("UPDATE transactions SET incoming_claimed = 1")
        db.execSQL("DROP INDEX index_transactions_tx_id_wallet_id")
        db.execSQL("CREATE UNIQUE INDEX index_transactions_event ON transactions(tx_id, wallet_id, event_key)")
        db.execSQL("CREATE TABLE history_cursors (address TEXT NOT NULL PRIMARY KEY, position INTEGER NOT NULL)")
    }
}

val TRANSFER_ATTEMPT_MIGRATION = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE transfer_attempts (
               requestId TEXT NOT NULL PRIMARY KEY, owner TEXT NOT NULL, sender TEXT NOT NULL,
               recipient TEXT NOT NULL, token TEXT NOT NULL, amount TEXT NOT NULL, txId TEXT NOT NULL,
               expiresAt INTEGER NOT NULL, accepted INTEGER NOT NULL, outcome TEXT
            )""",
        )
        db.execSQL(
            """CREATE UNIQUE INDEX index_transfer_attempts_owner_sender_recipient_token_amount
               ON transfer_attempts(owner, sender, recipient, token, amount)""",
        )
    }
}


val WALLET_SYNC_MIGRATION = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE balance_refresh (
                owner TEXT NOT NULL, address TEXT NOT NULL, token TEXT NOT NULL,
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL
            )""",
        )
        db.execSQL("CREATE UNIQUE INDEX index_balance_refresh_owner_address_token ON balance_refresh(owner, address, token)")
        db.execSQL("CREATE TABLE wallet_sync (owner TEXT NOT NULL PRIMARY KEY, lastSuccessAt INTEGER, unavailable INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE shown_notifications (eventId TEXT NOT NULL PRIMARY KEY)")
    }
}

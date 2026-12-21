package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val WALLET_HISTORY_INDEX_MIGRATION = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_transactions_wallet_id_timestamp_transaction_id " +
                "ON transactions (wallet_id, timestamp, transaction_id)",
        )
    }
}

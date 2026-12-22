package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val ACTIVE_WALLET_SELECTION_MIGRATION = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE active_wallet (
                id INTEGER NOT NULL PRIMARY KEY,
                wallet_id INTEGER,
                FOREIGN KEY(wallet_id) REFERENCES wallet_profile(id) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX index_active_wallet_wallet_id ON active_wallet (wallet_id)")
    }
}

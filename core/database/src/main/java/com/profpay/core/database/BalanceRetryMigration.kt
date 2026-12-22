package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val BALANCE_RETRY_MIGRATION = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE balance_refresh ADD COLUMN retryAt INTEGER NOT NULL DEFAULT 0")
    }
}

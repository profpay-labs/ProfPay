package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val WALLET_SYNC_STATUS_MIGRATION = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE wallet_sync ADD COLUMN balanceLastSuccessAt INTEGER")
        db.execSQL("ALTER TABLE wallet_sync ADD COLUMN balanceUnavailable INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE wallet_sync ADD COLUMN reserveAddress TEXT")
        db.execSQL("ALTER TABLE wallet_sync ADD COLUMN reserveLastSuccessAt INTEGER")
        db.execSQL("ALTER TABLE wallet_sync ADD COLUMN reserveUnavailable INTEGER NOT NULL DEFAULT 0")

        // Общий сбой нельзя приписать конкретному источнику. У резерва не было отдельной отметки.
        db.execSQL("UPDATE wallet_sync SET balanceLastSuccessAt = lastSuccessAt, unavailable = 0")
    }
}

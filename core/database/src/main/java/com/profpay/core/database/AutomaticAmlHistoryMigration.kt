package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val AUTOMATIC_AML_HISTORY_MIGRATION = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN auto_aml_claimed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE automatic_aml_jobs ADD COLUMN fromHistory INTEGER NOT NULL DEFAULT 0")
    }
}

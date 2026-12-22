package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val AUTOMATIC_AML_RETRY_MIGRATION = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE automatic_aml_jobs ADD COLUMN retryAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE automatic_aml_jobs SET retryAt = createdAt")
    }
}

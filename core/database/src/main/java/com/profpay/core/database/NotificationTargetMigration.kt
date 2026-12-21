package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val NOTIFICATION_TARGET_MIGRATION = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN transfer_wallet_id INTEGER")
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN transfer_sender TEXT")
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN transfer_recipient TEXT")
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN transfer_token TEXT")
        db.execSQL("ALTER TABLE shown_notifications ADD COLUMN transfer_amount TEXT")
    }
}

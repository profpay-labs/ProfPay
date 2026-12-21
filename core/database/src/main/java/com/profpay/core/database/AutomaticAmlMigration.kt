package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val AUTOMATIC_AML_MIGRATION = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `automatic_aml_jobs` (
                `txId` TEXT NOT NULL PRIMARY KEY, `walletId` INTEGER NOT NULL, `userId` INTEGER NOT NULL,
                `address` TEXT NOT NULL, `token` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                `submissionStarted` INTEGER NOT NULL,
                FOREIGN KEY(`walletId`) REFERENCES `wallet_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_automatic_aml_jobs_walletId_createdAt` " +
                "ON `automatic_aml_jobs` (`walletId`, `createdAt`)",
        )
    }
}

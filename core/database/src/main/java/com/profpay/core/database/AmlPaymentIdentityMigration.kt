package com.profpay.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val AML_PAYMENT_IDENTITY_MIGRATION = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE pending_aml_transactions ADD COLUMN address TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE pending_aml_transactions ADD COLUMN token TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE pending_aml_transactions ADD COLUMN payment_tx_id TEXT")
        db.execSQL("ALTER TABLE pending_aml_transactions ADD COLUMN payment_expires_at INTEGER")
        db.execSQL(
            """
            CREATE TABLE automatic_aml_jobs_new (
                txId TEXT NOT NULL, walletId INTEGER NOT NULL, userId INTEGER NOT NULL,
                address TEXT NOT NULL, token TEXT NOT NULL, createdAt INTEGER NOT NULL,
                submissionStarted INTEGER NOT NULL, retryAt INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (txId, address, token),
                FOREIGN KEY(walletId) REFERENCES wallet_profile(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO automatic_aml_jobs_new (txId, walletId, userId, address, token, createdAt, submissionStarted, retryAt)
            SELECT txId, walletId, userId, address, token, createdAt, submissionStarted, retryAt FROM automatic_aml_jobs
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE automatic_aml_jobs")
        db.execSQL("ALTER TABLE automatic_aml_jobs_new RENAME TO automatic_aml_jobs")
        db.execSQL("CREATE INDEX index_automatic_aml_jobs_walletId_createdAt ON automatic_aml_jobs (walletId, createdAt)")
    }
}

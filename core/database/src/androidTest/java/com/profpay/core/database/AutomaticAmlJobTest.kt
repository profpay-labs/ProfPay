package com.profpay.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AutomaticAmlJobTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val transfer = TransactionEntity(
        txId = "transfer",
        walletId = 1L,
        eventKey = "log:0",
        senderAddressId = null,
        receiverAddressId = null,
        senderAddress = "sender",
        receiverAddress = "receiver",
        type = 0,
        statusCode = 1,
        tokenName = "USDT",
        amount = BigInteger.valueOf(2_000_000),
        timestamp = 1L,
        status = "Success",
    )

    @get:Rule
    val migrations = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun migrationDoesNotQueuePreviouslyClaimedTransfers() = runBlocking {
        val name = "auto-aml-upgrade-${UUID.randomUUID()}"
        try {
            migrations.createDatabase(name, 5).use { sql ->
                sql.execSQL("INSERT INTO wallet_profile VALUES (1, 'Wallet', X'01', X'02')")
                sql.execSQL("INSERT INTO profile(user_id, active_tg_id) VALUES (7, 0)")
                sql.execSQL(
                    """
                    INSERT INTO transactions(tx_id, wallet_id, sender_address, receiver_address, event_key,
                                             token_name, amount, timestamp, status, status_code, incoming_claimed)
                    VALUES ('transfer', 1, 'sender', 'receiver', 'log:0', 'USDT', '2000000', 1, 'Success', 1, 1)
                    """.trimIndent(),
                )
            }

            migrations.runMigrationsAndValidate(
                name, 15, true, AUTOMATIC_AML_MIGRATION, WALLET_HISTORY_INDEX_MIGRATION,
                WALLET_SYNC_STATUS_MIGRATION, NOTIFICATION_TARGET_MIGRATION, ACTIVE_WALLET_SELECTION_MIGRATION,
                INCOMING_PUSH_MIGRATION, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()
            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                assertFalse(db.getTransactionsDao().recordIncoming(transfer, enqueueAml = true))
                assertEquals(1, db.getTransactionsDao().events(transfer.txId, 1).size)
                assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationPreservesSubmittedJobAndMakesItDue(): Unit = runBlocking {
        val name = "auto-aml-retry-${UUID.randomUUID()}"
        try {
            migrations.createDatabase(name, 12).use { sql ->
                sql.execSQL("INSERT INTO wallet_profile VALUES (1, 'Wallet', X'01', X'02')")
                sql.execSQL(
                    """
                    INSERT INTO automatic_aml_jobs (txId, walletId, userId, address, token, createdAt, submissionStarted)
                    VALUES ('transfer', 1, 7, 'receiver', 'USDT', 100, 1)
                    """.trimIndent(),
                )
            }

            migrations.runMigrationsAndValidate(name, 15, true, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION).close()
            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                val queue = db.getAutomaticAmlJobDao()
                assertTrue(queue.hasPending(1))
                assertTrue(queue.ready(1, 99, 20).isEmpty())

                val job = queue.ready(1, 100, 20).single()
                assertTrue(job.submissionStarted)
                assertEquals(100L, job.retryAt)
                assertEquals(transfer.txId, job.txId)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun duplicatePushAndRestartKeepOneJobAndOneSubmission() = runBlocking {
        val name = "auto-aml-queue-${UUID.randomUUID()}"
        try {
            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                seedWallet(db)
                val deliveries = List(3) {
                    async { db.getTransactionsDao().recordIncoming(transfer, enqueueAml = true) }
                }.awaitAll()
                assertEquals(1, deliveries.count { it })
                assertFalse(db.getAutomaticAmlJobDao().jobs(1, 20).single().submissionStarted)
            }

            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                val payment = PendingAmlTransactionEntity(txid = transfer.txId)
                val reserving = List(3) {
                    async { db.getPendingAmlTransactionDao().reservePayment(payment, automatic = true) }
                }.awaitAll()
                assertEquals(1, reserving.count { it != -1L })
                assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).single().submissionStarted)
            }

            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).single().submissionStarted)
                assertTrue(db.getPendingAmlTransactionDao().blockingPaymentId(transfer.txId) != null)
                assertEquals(-1L, db.getPendingAmlTransactionDao().reservePayment(
                    PendingAmlTransactionEntity(txid = transfer.txId), automatic = false,
                ))
                assertEquals(1, db.getTransactionsDao().events(transfer.txId, 1).size)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun failingToQueueTheJobRollsBackClaimingTheTransfer() = runBlocking {
        withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
            seedWallet(db)
            db.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_aml_job BEFORE INSERT ON automatic_aml_jobs
                BEGIN SELECT RAISE(ABORT, 'queue unavailable'); END
                """.trimIndent(),
            )

            val result = runCatching { db.getTransactionsDao().recordIncoming(transfer, enqueueAml = true) }

            assertTrue(result.isFailure)
            assertTrue(db.getTransactionsDao().events(transfer.txId, 1).isEmpty())
            assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).isEmpty())
        }
    }

    @Test
    fun manualPaymentMovesQueuedWorkToStatusChecksOnly() = runBlocking {
        withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
            seedWallet(db)
            assertTrue(db.getTransactionsDao().recordIncoming(transfer, enqueueAml = true))
            val payment = PendingAmlTransactionEntity(txid = transfer.txId)

            assertTrue(db.getPendingAmlTransactionDao().reservePayment(payment, automatic = false) != -1L)
            assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).single().submissionStarted)
            assertEquals(-1L, db.getPendingAmlTransactionDao().reservePayment(payment, automatic = true))
        }
    }

    private suspend fun seedWallet(db: AppDatabase) {
        db.getWalletProfileDao().insert(WalletProfileEntity(1L, "Wallet", byteArrayOf(1), byteArrayOf(2)))
        db.getProfileDao().insertNewProfile(ProfileEntity(userId = 7L))
    }

    private suspend fun withDatabase(db: AppDatabase, block: suspend (AppDatabase) -> Unit) {
        try {
            block(db)
        } finally {
            db.close()
        }
    }
}

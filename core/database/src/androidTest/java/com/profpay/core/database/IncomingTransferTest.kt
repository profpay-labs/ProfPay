package com.profpay.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.entities.wallet.WalletSync
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigInteger

class IncomingTransferTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dao = db.getTransactionsDao()
    private val transfer = TransactionEntity(
        txId = "a".repeat(64), walletId = 1, eventKey = "log:0",
        senderAddressId = null, receiverAddressId = null,
        senderAddress = "sender", receiverAddress = "receiver",
        type = 0, statusCode = 1,
        tokenName = "USDT", amount = BigInteger.TEN, timestamp = 1000, status = "Success",
    )

    @get:Rule
    val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun migrationPreservesExistingTransferWithoutRepeatingActions() {
        val name = "test-history-migration"
        migrations.createDatabase(name, 1).use { old ->
            old.execSQL(
                """INSERT INTO transactions(tx_id, sender_address, receiver_address, wallet_id, token_name,
                   amount, timestamp, status) VALUES ('old', 'from', 'to', 1, 'TRX', '100', 10, 'Success')"""
            )
        }
        migrations.runMigrationsAndValidate(name, 2, true, HISTORY_MIGRATION).use { migrated ->
            migrated.query("SELECT amount, event_key, incoming_claimed FROM transactions WHERE tx_id = 'old'").use {
                assertTrue(it.moveToFirst())
                assertEquals("100", it.getString(0))
                assertEquals("", it.getString(1))
                assertEquals(1, it.getInt(2))
            }
        }
    }

    @Test
    fun migrationKeepsCursorAndPreventsDuplicateRequestsAfterRestart() = runBlocking {
        val name = "test-transfer-restart"
        migrations.createDatabase(name, 2).use { old ->
            old.execSQL("INSERT INTO history_cursors(address,position) VALUES ('owner',42)")
        }

        migrations.runMigrationsAndValidate(
            name, 15, true, TRANSFER_ATTEMPT_MIGRATION, WALLET_SYNC_MIGRATION,
            TRANSFER_RESERVATION_MIGRATION, AUTOMATIC_AML_MIGRATION, WALLET_HISTORY_INDEX_MIGRATION,
            WALLET_SYNC_STATUS_MIGRATION, NOTIFICATION_TARGET_MIGRATION, ACTIVE_WALLET_SELECTION_MIGRATION,
            INCOMING_PUSH_MIGRATION, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
        ).close()
        val attempt = TransferAttempt("request", "owner", "from", "to", "TRX", "5", "tx", 1000)
        val first = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            assertEquals(42L, first.getTransactionsDao().historyPosition("owner"))
            val results = List(4) { i ->
                async { first.getTransferAttemptDao().claim(attempt.copy(requestId = "request-$i")) }
            }.awaitAll()
            assertEquals(1, results.count { it != -1L })
        } finally {
            first.close()
        }

        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val attempts = reopened.getTransferAttemptDao()
            assertEquals("tx", attempts.pending("owner").single().txId)
            assertEquals(-1L, attempts.claim(attempt.copy(txId = "other")))
            assertTrue(attempts.pending("other").isEmpty())
            assertTrue(attempts.claim(attempt.copy(owner = "other")) != -1L)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun syncQueueAndNotificationClaimsSurviveProcessRestart() = runBlocking {
        val name = "test-sync-restart"
        migrations.createDatabase(name, 3).use { old ->
            old.execSQL("INSERT INTO history_cursors(address, position) VALUES ('wallet', 71)")
            old.execSQL("""INSERT INTO transfer_attempts(requestId, owner, sender, recipient, token, amount,
                txId, expiresAt, accepted, outcome) VALUES ('key','wallet','a','b','TRX','1','tx',200,1,NULL)""")
        }
        migrations.runMigrationsAndValidate(
            name, 15, true, WALLET_SYNC_MIGRATION, TRANSFER_RESERVATION_MIGRATION,
            AUTOMATIC_AML_MIGRATION, WALLET_HISTORY_INDEX_MIGRATION,
            WALLET_SYNC_STATUS_MIGRATION, NOTIFICATION_TARGET_MIGRATION, ACTIVE_WALLET_SELECTION_MIGRATION,
            INCOMING_PUSH_MIGRATION, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
        ).close()

        val task = BalanceRefresh("wallet", "address", "USDT")
        val key = ShownNotification("tx:log:1")
        val first = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val sync = first.getWalletSyncDao()
            sync.save(WalletSync("wallet", 123L, false))
            sync.enqueue(listOf(task))
            val old = sync.pending("wallet").single()
            sync.enqueue(listOf(task))
            assertFalse(sync.complete(old, BigInteger.TEN))
            val claimed = List(4) { async { sync.claim(key) } }.awaitAll()
            assertEquals(1, claimed.count { it != -1L })
        } finally {
            first.close()
        }

        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val sync = reopened.getWalletSyncDao()
            assertEquals(71L, reopened.getTransactionsDao().historyPosition("wallet"))
            assertTrue(reopened.getTransferAttemptDao().pending("wallet").single().accepted)
            assertEquals(123L, sync.lastSuccess("wallet"))
            assertEquals(-1L, sync.claim(key))
            assertTrue(sync.claim(ShownNotification("tx:log:2")) != -1L)
            assertTrue(sync.pending("other").isEmpty())
            assertTrue(sync.complete(sync.pending("wallet").single(), BigInteger.TEN))
            assertTrue(sync.pending("wallet").isEmpty())
        } finally {
            reopened.close()
        }
    }

    @Test
    fun syncStatusMigrationRetainsKnownDatesWithoutAssigningTheOldError() = runBlocking {
        val name = "test-sync-status-migration"
        context.deleteDatabase(name)
        try {
            migrations.createDatabase(name, 7).use { old ->
                old.execSQL("INSERT INTO wallet_sync VALUES ('wallet', 123, 1)")
                old.execSQL("INSERT INTO history_cursors(address, position) VALUES ('wallet', 71)")
            }
            migrations.runMigrationsAndValidate(
                name, 15, true, WALLET_SYNC_STATUS_MIGRATION, NOTIFICATION_TARGET_MIGRATION,
                ACTIVE_WALLET_SELECTION_MIGRATION, INCOMING_PUSH_MIGRATION,
                BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()

            val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                val status = checkNotNull(upgraded.getWalletSyncDao().load("wallet"))

                assertEquals(123L, status.lastSuccessAt)
                assertEquals(123L, status.balanceLastSuccessAt)
                assertFalse(status.unavailable)
                assertFalse(status.balanceUnavailable)
                assertFalse(status.reserveUnavailable)
                assertNull(status.reserveAddress)
                assertNull(status.reserveLastSuccessAt)
                assertEquals(71L, upgraded.getTransactionsDao().historyPosition("wallet"))
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun partialStatusSurvivesHistoryMergeAndDismissal() = runBlocking {
        val attempts = db.getTransferAttemptDao()
        val attempt = TransferAttempt("request", "wallet", "sender", "receiver", "USDT", "10", transfer.txId, 1000)
        attempts.claim(attempt)
        dao.insertRow(transfer.copy(eventKey = "", statusCode = 0, status = "Pending", commission = BigInteger.ONE))
        attempts.finish(attempt.requestId, "ONLY_MAIN")
        attempts.recordPartial(attempt.requestId, 1, "ONLY_MAIN")
        attempts.dismiss(attempt.requestId)
        dao.mergeConfirmed(transfer)

        val row = dao.events(transfer.txId, 1).single()
        assertEquals("ONLY_MAIN", row.status)
        assertEquals(BigInteger.ZERO, row.commission)
        assertTrue(attempts.tracked(transfer.txId))
    }

    @Test
    fun feeOnlyKeepsTheActualChargeWhenTheMainPaymentFails() = runBlocking {
        val attempts = db.getTransferAttemptDao()
        val attempt = TransferAttempt("request", "wallet", "sender", "receiver", "USDT", "10", transfer.txId, 1000)
        attempts.claim(attempt)
        dao.insertRow(transfer.copy(eventKey = "", statusCode = 0, status = "Pending", commission = BigInteger.ONE))
        attempts.finish(attempt.requestId, "ONLY_COMMISSION")
        attempts.recordPartial(attempt.requestId, 2, "ONLY_COMMISSION")
        attempts.dismiss(attempt.requestId)

        val row = dao.events(transfer.txId, 1).single()
        assertEquals("ONLY_COMMISSION", row.status)
        assertEquals(2, row.statusCode)
        assertEquals(BigInteger.ONE, row.commission)
    }

    @After
    fun close() = db.close()

    @Test
    fun historyBeforePushStillAllowsOnlyOneAction() = runBlocking {
        dao.mergeConfirmed(transfer)
        val results = List(4) { async { dao.recordIncoming(transfer) } }.awaitAll()
        assertEquals(1, results.count { it })
        assertEquals(1, dao.events(transfer.txId, 1).size)
    }

    @Test
    fun historyPreservesLegacyPushAndSeparateLogs() = runBlocking {
        assertTrue(dao.recordIncoming(transfer.copy(eventKey = "")))
        dao.mergeConfirmed(transfer)
        val second = transfer.copy(eventKey = "log:1", amount = BigInteger.ONE)
        assertFalse(dao.recordIncoming(second))
        dao.mergeConfirmed(second)
        assertFalse(dao.recordIncoming(transfer))
        val rows = dao.events(transfer.txId, 1)
        assertEquals(mapOf("log:0" to BigInteger.TEN, "log:1" to BigInteger.ONE), rows.associate { it.eventKey to it.amount })
        assertEquals(2, rows.size)
    }

    @Test
    fun internalTransfersAreUniqueByHashAcrossHistoryAndConcurrentPushes() = runBlocking {
        val first = transfer.copy(eventKey = "internal:" + "ab".repeat(32), tokenName = "TRX")
        val second = first.copy(eventKey = "internal:" + "cd".repeat(32))
        dao.mergeConfirmed(first)
        val results = listOf(first, first, second, second).map { async { dao.recordIncoming(it) } }.awaitAll()
        dao.mergeConfirmed(second)
        dao.mergeConfirmed(first)
        assertEquals(1, results.count { it })
        val rows = dao.events(first.txId, first.walletId)
        assertEquals(2, rows.size)
        assertEquals(setOf(first.eventKey, second.eventKey), rows.map { it.eventKey }.toSet())
    }

    @Test
    fun legacyReservesUseTheSameRowForDisplayAndSync() = runBlocking {
        val reserves = db.getCentralAddressDao()
        val sync = db.getWalletSyncDao()

        // Порядок адресов в индексе противоположен порядку сохранения.
        val first = CentralAddressEntity("Tz-first", "public-1", "opaque-1")
        val second = CentralAddressEntity("Ta-other", "public-2", "opaque-2")
        reserves.insertNewCentralAddress(first)
        reserves.insertNewCentralAddress(second)

        assertEquals(first.address, reserves.getCentralAddress()?.address)
        assertEquals(first.address, reserves.observeMetadata("profpay.reserve.v1:").first()?.address)
        assertEquals(first.address, sync.central())
        assertEquals(first.address, sync.observeCentral().first())

        reserves.updateTrxBalance(BigInteger.TEN)
        val balances = reserves.all().associate { it.address to it.balance }

        assertEquals(mapOf(first.address to BigInteger.TEN, second.address to BigInteger.ZERO), balances)
    }

    @Test
    fun centralAddressAndWalletAreIndependent() = runBlocking {
        val central = transfer.copy(walletId = 0, tokenName = "TRX", eventKey = "trx")
        dao.mergeConfirmed(central)
        assertTrue(dao.recordIncoming(central))
        assertTrue(dao.recordIncoming(central.copy(walletId = 1)))
        assertFalse(dao.recordIncoming(central))
    }
}

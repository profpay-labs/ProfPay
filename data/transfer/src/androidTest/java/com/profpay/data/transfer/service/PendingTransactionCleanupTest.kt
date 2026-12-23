package com.profpay.data.transfer.service

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.PendingTransactionEntity
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.data.transfer.repository.local.PendingTransactionLocalRepositoryImpl
import com.profpay.domain.transfer.usecase.CleanupExpiredTransactions
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import java.math.BigInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PendingTransactionCleanupTest {
    private lateinit var db: AppDatabase
    private lateinit var cleanup: CleanupExpiredTransactions
    private lateinit var pushFailure: TransferPushFailure
    private lateinit var transfers: ConfirmedTransferStore

    private val pending get() = db.getPendingTransactionDao()
    private val history get() = db.getTransactionsDao()
    private val tokens get() = db.getTokenDao()
    private var tokenId = 0L

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val pendingTransactions = PendingTransactionLocalRepositoryImpl(pending)
        cleanup = CleanupExpiredTransactions(pendingTransactions)
        pushFailure = TransferPushFailure(db, pendingTransactions)
        transfers = ConfirmedTransferStore(db)

        db.getWalletProfileDao().insert(WalletProfileEntity(1, "Wallet", byteArrayOf(), byteArrayOf()))
        db.getAddressDao().insert(AddressEntity(1, 1, "Tron", "sender", "public", true, 0, 0))
        tokenId = tokens.insert(TokenEntity(addressId = 1, tokenName = "TRX", balance = BigInteger.TEN))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun concurrentCleanupAndConfirmationPreserveTheHistoryIdInBothOrders() = runBlocking {
        for (cleanupFirst in listOf(true, false)) {
            val txId = if (cleanupFirst) "cleanup-first" else "confirmation-first"
            val original = reserve(txId)
            val locked = CompletableDeferred<Unit>()
            val allowCommit = CompletableDeferred<Unit>()

            suspend fun complete(clean: Boolean) {
                if (clean) {
                    cleanup()
                    if (cleanupFirst) {
                        val expired = history.events(txId, 1).single()
                        assertEquals(original.transactionId, expired.transactionId)
                        assertEquals(TransactionStatusCode.UNKNOWN.code, expired.statusCode)
                    }
                } else {
                    transfers.saveFromTron(
                        ConfirmedOperation(txId, "trx", "sender", "recipient", "TRX", BigInteger.ONE, 100),
                    )
                }
            }

            val first = async {
                db.withTransaction {
                    locked.complete(Unit)
                    allowCommit.await()
                    complete(cleanupFirst)
                }
            }
            locked.await()

            val second = async(start = CoroutineStart.UNDISPATCHED) { complete(!cleanupFirst) }
            try {
                assertFalse(second.isCompleted)
            } finally {
                allowCommit.complete(Unit)
            }

            first.await()
            second.await()
            assertFalse(pushFailure.record(txId))

            val confirmed = history.events(txId, 1).single()
            assertEquals(original.transactionId, confirmed.transactionId)
            assertEquals(TransactionStatusCode.SUCCESS.code, confirmed.statusCode)
            assertEquals("trx", confirmed.eventKey)
            assertFalse(pending.pendingTransactionIsExistsByTxId(txId))
        }
    }

    @Test
    fun cleanupPreservesOtherRowsForTheSameHashAndReservationsStillInUse() = runBlocking {
        val expired = reserve("shared-hash")
        history.insertRow(expired.copy(transactionId = null, walletId = 2))
        history.insertRow(
            expired.copy(
                transactionId = null,
                status = "Success",
                statusCode = TransactionStatusCode.SUCCESS.code,
                eventKey = "attached",
            ),
        )
        val otherWallet = history.events(expired.txId, 2).single()
        val confirmed = history.events(expired.txId, 1).single { it.eventKey == "attached" }

        val tracked = reserve("tracked")
        db.getTransferAttemptDao().claim(
            TransferAttempt("request", "sender", "sender", "recipient", "TRX", "1", tracked.txId, 100),
        )
        val fresh = reserve("fresh")
        pending.insert(reservation(fresh.txId).copy(timestamp = System.currentTimeMillis(), amount = BigInteger.TWO))

        cleanup()

        val rows = history.events(expired.txId, 1)
        assertEquals(2, rows.size)
        assertEquals(confirmed, rows.single { it.eventKey == "attached" })
        val unknown = rows.single { it.eventKey.isEmpty() }
        assertEquals(expired.transactionId, unknown.transactionId)
        assertEquals(TransactionStatusCode.UNKNOWN.code, unknown.statusCode)
        assertEquals(otherWallet, history.events(expired.txId, 2).single())

        assertFalse(pending.pendingTransactionIsExistsByTxId(expired.txId))
        assertTrue(pending.pendingTransactionIsExistsByTxId(tracked.txId))
        assertEquals(tracked, history.events(tracked.txId, 1).single())
        assertEquals(fresh, history.events(fresh.txId, 1).single())
        assertEquals(listOf(BigInteger.ONE, BigInteger.TWO), tokens.reservedAmounts(tokenId).sorted())
    }

    @Test
    fun failedReservationDeleteRollsBackAndCanBeRetried() = runBlocking {
        val original = reserve("delete-failed")
        db.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER reject_reservation_delete BEFORE DELETE ON pending_transaction
            BEGIN
                SELECT RAISE(ABORT, 'test rollback');
            END
            """.trimIndent(),
        )

        val error = runCatching { cleanup() }.exceptionOrNull()

        assertTrue(error is SQLiteConstraintException)
        assertEquals(original, history.events(original.txId, 1).single())
        assertTrue(pending.pendingTransactionIsExistsByTxId(original.txId))

        db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_reservation_delete")
        cleanup()

        val expired = history.events(original.txId, 1).single()
        assertEquals(original.transactionId, expired.transactionId)
        assertEquals(TransactionStatusCode.UNKNOWN.code, expired.statusCode)
        assertFalse(pending.pendingTransactionIsExistsByTxId(original.txId))
    }

    @Test
    fun lateFailureResolvesTheSameExpiredHistoryRow() = runBlocking {
        val original = reserve("late-failure")
        cleanup()

        assertTrue(pushFailure.record(original.txId))

        val failed = history.events(original.txId, 1).single()
        assertEquals(original.transactionId, failed.transactionId)
        assertEquals(TransactionStatusCode.FAILED.code, failed.statusCode)
    }

    private suspend fun reserve(txId: String): TransactionEntity {
        history.insertRow(
            TransactionEntity(
                txId = txId,
                senderAddressId = 1,
                receiverAddressId = null,
                senderAddress = "sender",
                receiverAddress = "recipient",
                walletId = 1,
                tokenName = "TRX",
                amount = BigInteger.ONE,
                timestamp = 1,
                status = "Pending",
                type = TransactionType.SEND.code,
                statusCode = TransactionStatusCode.PENDING.code,
            ),
        )
        pending.insert(reservation(txId))

        return history.events(txId, 1).single()
    }

    private fun reservation(txId: String) =
        PendingTransactionEntity(tokenId = tokenId, txid = txId, amount = BigInteger.ONE, timestamp = 1)
}

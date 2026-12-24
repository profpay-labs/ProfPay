package com.profpay.data.transfer.service

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.CreateTransferParams
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferRequestStatus
import com.profpay.domain.transfer.model.TransferRequestStatus.State
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TransferRecoveryRoomTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("submitted_transfers", Context.MODE_PRIVATE)
    private val databaseName = "transfer-recovery-test"
    private val attempt = TransferAttempt("request", "owner", "sender", "recipient", "TRX", "11", "tx", 100_000)
    private var canonicalUnavailable = false
    private var status = TransferRequestStatus("request", State.PROCESSING, "tx", null)
    private lateinit var db: AppDatabase
    private lateinit var recovery: TransferRecovery

    private val auth = object : WalletAuthProvider {
        override fun getWalletAddress() = "owner"
        override fun hasWallet() = true
        override suspend fun awaitWalletAddress(walletId: Long) = getWalletAddress()
        override fun signPayload(payload: String) = error("No signing during recovery")
    }

    private val repository = object : TransferRepository {
        override suspend fun getRequestStatus(requestId: String): Result<TransferRequestStatus> {
            if (requestId == "canonical" && canonicalUnavailable) {
                return Result.failure(java.io.IOException("Status temporarily unavailable"))
            }

            return Result.success(
                if (status.requestId == requestId) status else TransferRequestStatus(requestId, State.NOT_FOUND, null, null),
            )
        }
        override suspend fun createTransfer(
            params: CreateTransferParams,
            walletAddress: String,
            isAuthorized: () -> Boolean,
        ) = error("Unexpected submission")
        override suspend fun estimateCommission(params: EstimateCommissionParams) = error("Unexpected estimate")
    }

    private fun openDatabase() {
        db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
        recovery = TransferRecovery(db, repository, TransferRequestStore(context, db, Dispatchers.IO), auth)
    }

    @Before
    fun setUp() = runBlocking {
        context.deleteDatabase(databaseName)
        openDatabase()
        db.getProfileDao().insertNewProfile(ProfileEntity(userId = 7))
        db.getAddressDao().insert(AddressEntity(1, 1, "Tron", "owner", "owner-public", true, 0, 0))
        db.getAddressDao().insert(AddressEntity(2, 1, "Tron", "sender", "sender-public", false, 1, 1))
        db.getTokenDao().insertAll(listOf(TokenEntity(addressId = 2, tokenName = "TRX", balance = BigInteger.valueOf(11))))
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(databaseName)

        check(preferences.editAndCommit { clear() })
    }

    @Test
    fun onlyOneAttemptSurvivesRestartAndRepeatShowsStatusUntilAcknowledged() = runBlocking {
        val claims = List(3) { index ->
            async { recovery.begin(attempt.copy(requestId = "id-" + index), BigInteger.TEN, BigInteger.ONE) }
        }.awaitAll()
        assertEquals(1, claims.count { it })

        val saved = db.getTransferAttemptDao().pending("owner").single()
        val row = db.getTransactionsDao().events("tx", 1).single()
        assertEquals("11", saved.amount)
        assertEquals(BigInteger.TEN, row.amount)
        assertEquals(BigInteger.ONE, row.commission)
        assertTrue(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId("tx"))
        db.close()

        openDatabase()
        status = status.copy(requestId = saved.requestId, state = State.CONFIRMED)
        assertTrue(recovery.reconcile("owner"))
        assertFalse(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId("tx"))
        assertEquals(1, db.getTransactionsDao().events("tx", 1).single().statusCode)
        assertEquals("sender", db.getWalletSyncDao().pending("owner").single().address)

        val previous = recovery.previous("owner", "sender", "recipient", "TRX", BigInteger.valueOf(11))
        assertEquals(TransferUiResult.Previous(saved.requestId, TransferOutcome.CONFIRMED), previous)
        assertFalse(recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE))
        recovery.acknowledge(saved.requestId)
        assertNull(recovery.previous("owner", "sender", "recipient", "TRX", BigInteger.valueOf(11)))
    }

    @Test
    fun failedHistoryInsertRollsBackReservationAndAttempt() = runBlocking {
        val invalid = attempt.copy(sender = "missing")
        val error = runCatching { recovery.begin(invalid, BigInteger.TEN, BigInteger.ONE) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(db.getTransferAttemptDao().pending("owner").isEmpty())
        assertFalse(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId("tx"))
        assertTrue(db.getTransactionsDao().events("tx", 1).isEmpty())
    }

    @Test
    fun migrationIsIdempotentAndScopedToTheActiveProfileAndWallet() = runBlocking {
        val key = "7:sender:recipient:TRX:11"
        val otherUser = "8:sender:recipient:TRX:11"
        val otherWallet = "7:another:recipient:TRX:11"
        val value = "request|tx|100000|1000"

        check(preferences.editAndCommit {
            putString(key, value)
            putString(otherUser, value)
            putString(otherWallet, value)
        })

        val pending = recovery.previous("owner", "sender", "recipient", "TRX", BigInteger.valueOf(11))
        assertEquals(TransferUiResult.Pending("request"), pending)
        assertFalse(preferences.contains(key))

        // Имитируем остановку после записи в Room, но до удаления старого значения.
        check(preferences.editAndCommit { putString(key, value) })
        assertTrue(recovery.reconcile("owner"))
        assertEquals(setOf(otherUser, otherWallet), preferences.all.keys)
        assertEquals(attempt.copy(accepted = true), db.getTransferAttemptDao().pending("owner").single())
    }

    @Test
    fun anAcceptedTransferIsNotReleasedByAnExpiredMissingResponse() = runBlocking {
        assertTrue(recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE))
        recovery.accepted(attempt, "request")
        assertFalse(recovery.discardUnsubmitted(attempt, walletId = 1))

        status = TransferRequestStatus("request", State.NOT_FOUND, null, null, checkedAtMs = 200_000)
        assertTrue(recovery.reconcile("owner"))
        assertTrue(db.getTransferAttemptDao().pending("owner").single().accepted)

        status = TransferRequestStatus("request", State.PARTIAL, "tx", "FAILED", "CONFIRMED")
        assertTrue(recovery.reconcile("owner"))
        val row = db.getTransactionsDao().events("tx", 1).single()
        assertEquals("ONLY_COMMISSION", row.status)
        assertEquals(BigInteger.ONE, row.commission)
        assertFalse(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId("tx"))
    }

    @Test
    fun expiredConfirmationRollsBackReservationAndLeavesOtherHistoryIntact() = runBlocking {
        val transactions = db.getTransactionsDao()
        val otherWallet = TransactionEntity(
            txId = "tx", walletId = 2, tokenName = "TRX",
            senderAddressId = null, receiverAddressId = null,
            senderAddress = "sender", receiverAddress = "recipient",
            amount = BigInteger.TEN, commission = BigInteger.ZERO,
            timestamp = 1, status = "Success", statusCode = 1, type = 0,
        )
        transactions.insertRow(otherWallet)
        assertTrue(recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE))

        assertTrue(recovery.discardUnsubmitted(attempt, walletId = 1))

        assertNull(db.getTransferAttemptDao().byId(attempt.requestId))
        assertFalse(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId(attempt.txId))
        assertTrue(transactions.events(attempt.txId, 1).isEmpty())
        assertEquals(1, transactions.events(attempt.txId, 2).single().statusCode)
        assertTrue(recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE))
    }

    @Test
    fun authorizationIsCheckedAgainBeforeCommittingTheReservation() = runBlocking {
        var checks = 0
        val failure = runCatching {
            recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE) { ++checks == 1 }
        }.exceptionOrNull()

        assertEquals(TransferError.ConfirmationExpired, failure)
        assertNull(db.getTransferAttemptDao().byId(attempt.requestId))
        assertFalse(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId(attempt.txId))
        assertTrue(db.getTransactionsDao().events(attempt.txId, 1).isEmpty())
    }

    @Test
    fun canonicalRequestSurvivesUnavailableStatusAndDatabaseRestart() = runBlocking {
        assertTrue(recovery.begin(attempt, BigInteger.TEN, BigInteger.ONE))
        val historyId = checkNotNull(db.getTransactionsDao().events(attempt.txId, 1).single().transactionId)
        canonicalUnavailable = true
        recovery.accepted(attempt, "canonical")
        db.close()

        openDatabase()
        assertTrue(recovery.reconcile("owner"))
        assertEquals("canonical", db.getTransferAttemptDao().pending("owner").single().canonicalId)

        canonicalUnavailable = false
        status = status.copy(requestId = "canonical", txId = "other", state = State.CONFIRMED)
        assertTrue(recovery.reconcile("owner"))
        assertEquals(1, db.getTransferAttemptDao().pending("owner").size)

        status = status.copy(txId = "tx")
        assertTrue(recovery.reconcile("owner"))
        assertEquals("CONFIRMED", db.getTransferAttemptDao().byId("request")?.outcome)
        assertEquals(historyId, db.getTransactionsDao().events(attempt.txId, 1).single().transactionId)
    }

    @Test
    fun aConfirmedReceiptCannotBeSweptTwice() = runBlocking {
        val dao = db.getTransactionsDao()
        val incoming = TransactionEntity(
            txId = "deposit", walletId = 1, tokenName = "TRX",
            senderAddress = "third-party", receiverAddress = "sender",
            senderAddressId = null, receiverAddressId = 2,
            amount = BigInteger.valueOf(11), commission = BigInteger.ZERO,
            timestamp = 1, status = "Success", statusCode = 1, type = 0,
        )
        assertTrue(dao.insertIfMissing(incoming))

        val receiptId = checkNotNull(dao.events("deposit", 1).single().transactionId)
        val sweep = attempt.copy(sourceTransactionId = receiptId)
        assertTrue(recovery.begin(sweep, BigInteger.TEN, BigInteger.ONE))

        status = status.copy(state = State.CONFIRMED)
        assertTrue(recovery.reconcile("owner"))
        recovery.acknowledge(sweep.requestId)
        assertTrue(checkNotNull(dao.transactionForReceipt(receiptId)).isProcessed)

        val next = sweep.copy(requestId = "second", txId = "second")
        val error = runCatching { recovery.begin(next, BigInteger.TEN, BigInteger.ONE) }.exceptionOrNull()
        assertTrue(error is com.profpay.domain.transfer.exception.TransferError.ValidationError)
    }

    @Test
    fun reservationsIncludeTheFeeAndRejectASecondDebitOverBalance() = runBlocking {
        val first = attempt.copy(amount = "8")
        val second = attempt.copy(amount = "4", requestId = "second", txId = "other")

        assertTrue(recovery.begin(first, BigInteger.valueOf(7), BigInteger.ONE))
        val error = runCatching { recovery.begin(second, BigInteger.valueOf(3), BigInteger.ONE) }.exceptionOrNull()

        assertTrue(error is com.profpay.domain.transfer.exception.TransferError.AmountExceedsBalance)
        assertEquals(1, db.getTransferAttemptDao().pending("owner").size)
    }
}

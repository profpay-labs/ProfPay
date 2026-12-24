package com.profpay.wallet.workers

import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionType
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.data.aml.service.AutomaticAmlQueue
import com.profpay.data.config.repository.AutoAmlPreferences
import com.profpay.data.config.repository.AutoAmlSettingsRepositoryImpl
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.wallet.ActiveWalletManager
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

class AutomaticAmlRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "auto-aml-recovery-${UUID.randomUUID()}"
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private lateinit var db: AppDatabase
    private lateinit var lock: AppLockManager
    private val wallets = Mockito.mock(ActiveWalletManager::class.java)
    private val auth = Mockito.mock(WalletAuthProvider::class.java)
    private var report: Result<AmlReport> = Result.failure(AmlError.ReportNotFound(TRANSFER))
    private var reportReads = 0
    private var paymentsSent = 0
    private var now = 0L

    private val reports = GetAmlReportUseCase(object : AmlRepository by Mockito.mock(AmlRepository::class.java) {
        override suspend fun getAmlReport(
            txHash: String,
            address: String,
            userId: Long,
            tokenName: String,
            authorization: AmlRequestAuthorization,
            paymentTxId: String?,
            paymentExpiresAtMillis: Long?,
        ): Result<AmlReport> {
            assertEquals(TRANSFER, txHash)
            assertEquals(RECEIVER, address)
            assertEquals(7L, userId)
            assertTrue(authorization.isCurrent())

            if (paymentsSent > 0) assertEquals("test-payment", paymentTxId)

            reportReads++
            return report
        }
    })
    private val payments = object : PayAmlReport {
        override suspend fun quote(authorization: AmlRequestAuthorization): AmlPaymentQuote =
            error("Unused in the test")

        override suspend fun pay(
            address: String,
            txId: String,
            tokenName: String?,
            confirmedQuote: AmlPaymentQuote?,
            automatic: Boolean,
            authorization: AmlRequestAuthorization,
            canSubmit: () -> Boolean,
        ): AmlPaymentOutcome {
            assertEquals(TRANSFER, txId)
            assertTrue(automatic && authorization.isCurrent() && canSubmit())
            val payment = PendingAmlTransactionEntity(
                txid = txId, address = address, token = requireNotNull(tokenName),
                paymentTxId = "test-payment", paymentExpiresAtMillis = now + 60_000,
            )
            val id = db.getPendingAmlTransactionDao().reservePayment(payment, automatic)
            assertTrue(id > 0)

            paymentsSent++
            return AmlPaymentOutcome.Accepted
        }
    }

    @Before
    fun setUp() = runBlocking {
        reopen()
        Mockito.`when`(wallets.activeWalletSelection).thenReturn(MutableStateFlow(ActiveWalletManager.Selection(1L)))
        Mockito.`when`(auth.awaitWalletAddress(1L)).thenReturn("root")
        Mockito.`when`(auth.getWalletAddress()).thenReturn("root")
        db.getWalletProfileDao().insert(WalletProfileEntity(1L, "Wallet", byteArrayOf(), byteArrayOf()))
        db.getProfileDao().insertNewProfile(ProfileEntity(userId = 7L))
        val receiverId = db.getAddressDao().insert(AddressEntity(null, 1, "Tron", RECEIVER, "public", false, 1, 1))
        val operation = TransactionEntity(
            txId = TRANSFER,
            walletId = 1L,
            eventKey = "log:0",
            senderAddressId = null,
            receiverAddressId = receiverId,
            senderAddress = "sender",
            receiverAddress = RECEIVER,
            type = TransactionType.RECEIVE.index,
            tokenName = "USDT",
            amount = BigInteger.valueOf(2_000_000),
            timestamp = 1L,
            status = "Success",
            statusCode = 1,
        )
        assertTrue(db.getTransactionsDao().recordIncoming(operation, enqueueAml = true))
        now = db.getAutomaticAmlJobDao().jobs(1, 20).single().createdAt
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteSharedPreferences(name)
        context.deleteDatabase(name)
    }

    @Test
    fun findsTheReportAfterRestartWithoutAPushOrANewPayment() = runBlocking {
        assertTrue(runQueue())
        val originalPayment = db.getPendingAmlTransactionDao().blockingPaymentId(TRANSFER)
        assertTrue(originalPayment != null)

        now += 60_000
        reopen()
        report = Result.success(AmlReport(0L, "", 0.0, AmlStatus.PENDING, emptyList(), 0L, delayed = true))
        assertTrue(runQueue())
        assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).single().submissionStarted)

        now += 2 * 24 * 60 * 60 * 1_000L
        reopen()
        preferences.edit(commit = true) { putBoolean(AutoAmlPreferences.ENABLED_KEY, false) }
        report = Result.failure(AmlError.ReportNotFound(TRANSFER))
        assertTrue(runQueue())

        now += 60_000
        report = Result.success(AmlReport(2L, "ready-report", 12.0, AmlStatus.SUCCESS, emptyList(), 1L))
        assertFalse(runQueue())

        assertEquals(1, paymentsSent)
        assertEquals(4, reportReads)
        assertTrue(db.getAutomaticAmlJobDao().jobs(1, 20).isEmpty())
        assertEquals(originalPayment, db.getPendingAmlTransactionDao().blockingPaymentId(TRANSFER))
        db.openHelper.readableDatabase.query(
            "SELECT is_successful FROM pending_aml_transactions WHERE tx_id = ?",
            arrayOf(TRANSFER),
        ).use { cursor ->
            assertEquals(1, cursor.count)
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    private fun reopen() {
        if (::db.isInitialized) db.close()
        db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        lock = AppLockManager(Mockito.mock(PinManager::class.java)).apply { unlock() }
    }

    private suspend fun runQueue(): Boolean {
        val receipts = Mockito.mock(TransferReceiptVerifier::class.java)
        val claim = TransferClaim(TRANSFER, "log:0", "sender", RECEIVER, "USDT", 2_000_000.toBigInteger(), 1L)
        Mockito.`when`(receipts.verify(claim)).thenReturn(TransferVerification.Confirmed("log:0"))

        return AutomaticAmlQueue(
            db, wallets, lock, auth, reports, payments, receipts, WalletPrivacy { false },
            AutoAmlSettingsRepositoryImpl(preferences),
            NotificationDelivery(db), AutomaticAmlQueue.Notifications { _, _ -> true },
        ).drain { now }
    }

    private companion object {
        const val TRANSFER = "test-incoming"
        const val RECEIVER = "receiver"
    }
}

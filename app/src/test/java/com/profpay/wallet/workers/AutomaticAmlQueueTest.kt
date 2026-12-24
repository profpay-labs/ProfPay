package com.profpay.wallet.workers

import android.content.Context
import android.content.SharedPreferences
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.database.dao.TransactionsDao
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.core.database.dao.wallet.AutomaticAmlJobDao
import com.profpay.core.database.dao.wallet.PendingAmlTransactionDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.AutomaticAmlJob
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.data.aml.service.AutomaticAmlQueue
import com.profpay.data.config.repository.AutoAmlPreferences
import com.profpay.data.config.repository.AutoAmlSettingsRepositoryImpl
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.notification.WalletQueueNotifications
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AutomaticAmlQueueTest {
    private val job = AutomaticAmlJob("transfer", 1, 7, "receiving-cell", "USDT", System.currentTimeMillis())
    private var stored: AutomaticAmlJob? = job
    private var now = job.createdAt
    private val jobs = mockk<AutomaticAmlJobDao>()
    private val pendingPayments = mockk<PendingAmlTransactionDao>(relaxUnitFun = true)
    private val sync = mockk<WalletSyncDao>()
    private val profiles = mockk<ProfileDao>()
    private val addresses = mockk<AddressDao>()
    private val database = mockk<AppDatabase>()
    private val context = mockk<Context>()
    private val preferences = mockk<SharedPreferences>()
    private val wallet = MutableStateFlow(ActiveWalletManager.Selection(1))
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns wallet
    }
    private val auth = mockk<WalletAuthProvider> {
        coEvery { awaitWalletAddress(1) } returns "root"
        every { getWalletAddress() } returns "root"
    }
    private val lock = AppLockManager(mockk()).apply { unlock() }
    private val reports = mockk<GetAmlReportUseCase>()
    private val payments = mockk<PayAmlReport>()
    private val receipts = mockk<TransferReceiptVerifier>()

    @BeforeEach
    fun setUp() {
        mockkObject(EmergencyPrivacy, NotificationUtils)
        every { EmergencyPrivacy.active(context) } returns false
        every { preferences.registerOnSharedPreferenceChangeListener(any()) } returns Unit
        every { preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true) } returns true
        every { database.getAutomaticAmlJobDao() } returns jobs
        every { database.getProfileDao() } returns profiles
        every { database.getAddressDao() } returns addresses
        val transactions = mockk<TransactionsDao>()
        every { database.getTransactionsDao() } returns transactions
        val deposit = TransactionEntity(
            txId = job.txId, walletId = job.walletId, eventKey = "log:0",
            senderAddressId = null, receiverAddressId = 2L,
            senderAddress = "sender", receiverAddress = job.address, tokenName = job.token,
            amount = 2_000_000.toBigInteger(), timestamp = job.createdAt, status = "Success",
            type = 0, statusCode = 1,
        )
        coEvery { transactions.events(job.txId, job.walletId) } returns listOf(deposit)
        coEvery { receipts.verify(any()) } returns TransferVerification.Confirmed(deposit.eventKey)
        every { database.getPendingAmlTransactionDao() } returns pendingPayments
        every { database.getWalletSyncDao() } returns sync
        every { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) } returns true
        coEvery { sync.claim(any()) } returns 1L
        coEvery { sync.acknowledgeNotification(any()) } returns Unit
        coEvery { pendingPayments.blockingPayment(job.txId, job.address, job.token) } returns null
        coEvery { pendingPayments.markAutomaticSubmissionStarted(job.txId, job.address, job.token) } answers {
            stored = stored?.copy(submissionStarted = true)
            1
        }

        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 7)
        coEvery { addresses.getAddressEntityByAddress(job.address) } returns
            AddressEntity(2, job.walletId, "Tron", job.address, "public", false, 1, 1)
        coEvery { jobs.ready(job.walletId, any(), any()) } answers {
            listOfNotNull(stored?.takeIf { it.retryAt <= secondArg<Long>() })
        }
        coEvery { jobs.hasPending(job.walletId) } answers { stored != null }
        coEvery { jobs.defer(job.txId, job.address, job.token, any()) } answers { stored = stored?.copy(retryAt = arg(3)) }
        coEvery { jobs.remove(job.txId, job.address, job.token) } answers { stored = null }
        coEvery { jobs.removeUnsubmitted() } answers {
            if (stored?.submissionStarted == false) stored = null
        }
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.failure(AmlError.ReportNotFound(job.txId))
    }

    @AfterEach
    fun tearDown() = unmockkObject(EmergencyPrivacy, NotificationUtils)

    @Test
    fun restartBeforeSubmissionProcessesTheStoredJob() = runTest {
        lock.lock()
        assertFalse(drain())

        lock.unlock()
        coEvery { payments.pay(job.address, job.txId, job.token, null, true, any(), any()) } coAnswers {
            assertTrue(arg<() -> Boolean>(6).invoke())
            AmlPaymentOutcome.Accepted
        }

        assertTrue(drain())

        assertTrue(checkNotNull(stored).submissionStarted)
        assertEquals(now + 60_000L, checkNotNull(stored).retryAt)
        coVerify(exactly = 1) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun restartKeepsUnverifiedDepositWithoutStartingPayment() = runTest {
        coEvery { receipts.verify(any()) } returns TransferVerification.Unavailable

        assertTrue(drain())

        assertFalse(checkNotNull(stored).submissionStarted)
        assertEquals(now + 60_000L, checkNotNull(stored).retryAt)
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun lostPaymentResponseChecksServerAfterRestartWithoutSendingAgain() = runTest {
        coEvery { payments.pay(job.address, job.txId, job.token, null, true, any(), any()) } answers {
            stored = job.copy(submissionStarted = true)
            AmlPaymentOutcome.Pending
        }

        assertTrue(drain())

        // Срок запуска оплаты прошёл, но уже отправленная заявка всё ещё ждёт серверного результата.
        now += 2 * 24 * 60 * 60 * 1_000L
        assertTrue(drain())
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(1L, "", 0.0, AmlStatus.PENDING, emptyList(), 1L))
        now += 60_000
        assertTrue(drain())

        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(1L, "", -1.0, AmlStatus.SUCCESS, emptyList(), 1L))
        now += 60_000
        assertTrue(drain())

        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(1L, "report", 11.0, AmlStatus.SUCCESS, emptyList(), 1L))
        now += 60_000
        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 1) { pendingPayments.markAsSuccessful(job.txId, job.address, job.token) }
        coVerify(exactly = 1) { sync.claim(match { it.eventId == "aml-ok:${job.txId}:${job.address}:${job.token}" }) }
        coVerify(exactly = 1) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 5) { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) }
    }

    @Test
    fun readyReportReusesTheNotificationTagAfterTheDeliveryAcknowledgementFails() = runTest {
        val key = "aml-ok:${job.txId}:${job.address}:${job.token}"
        var savedNotice: ShownNotification? = null
        var loseAcknowledgement = true
        stored = job.copy(submissionStarted = true)
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(1L, "report", 11.0, AmlStatus.SUCCESS, emptyList(), 1L))
        coEvery { sync.claim(any()) } answers {
            if (savedNotice == null) {
                savedNotice = firstArg()
                1L
            } else {
                -1L
            }
        }
        coEvery { sync.shownNotification(key) } answers { savedNotice }
        coEvery { sync.acknowledgeNotification(key) } answers {
            if (loseAcknowledgement) throw IOException("Delivery acknowledgement failed")

            savedNotice = savedNotice?.copy(pendingDeliveryId = null)
        }

        assertTrue(runCatching { drain() }.exceptionOrNull() is IOException)
        val firstTag = checkNotNull(savedNotice?.pendingDeliveryId)
        loseAcknowledgement = false
        assertFalse(drain())

        assertNull(stored)
        assertNull(savedNotice?.pendingDeliveryId)
        verify(exactly = 2) {
            NotificationUtils.showNotification(context, any(), any(), any(), key, firstTag)
        }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun observedRemotePaymentRemainsStatusOnlyAcrossNotFoundAndOptOut() = runTest {
        val requestPending = Result.success(AmlReport(0L, "", 0.0, AmlStatus.PENDING, emptyList(), 0L))
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns requestPending
        assertTrue(drain())
        assertTrue(checkNotNull(stored).submissionStarted)

        every { preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true) } returns false
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.failure(AmlError.ReportNotFound(job.txId))
        now += 60_000

        assertTrue(drain())
        assertTrue(checkNotNull(stored).submissionStarted)
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun manualReviewDefersStatusChecksWithoutSubmittingAnotherPayment() = runTest {
        val review = AmlReport(0L, "", 0.0, AmlStatus.REVIEW_REQUIRED, emptyList(), 0L)
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(review)

        assertTrue(drain())
        val waiting = checkNotNull(stored)
        assertTrue(waiting.submissionStarted)
        assertEquals(now + 3_600_000L, waiting.retryAt)
        coVerify(exactly = 1) { sync.claim(match { it.eventId == "aml-auto:${job.txId}" }) }

        now = waiting.retryAt - 1
        assertTrue(drain())
        coVerify(exactly = 1) { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) }

        now = waiting.retryAt
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.failure(AmlError.ReportNotFound(job.txId))
        assertTrue(drain())

        assertTrue(checkNotNull(stored).submissionStarted)
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun reportErrorOnlyClosesTheMatchingLocalPaymentAttempt() = runTest {
        val attempt = PendingAmlTransactionEntity(
            id = 42L,
            txid = job.txId,
            address = job.address,
            token = job.token,
            paymentTxId = "current-payment",
        )
        val failed = AmlReport(0L, "", 0.0, AmlStatus.ERROR, emptyList(), 0L, paymentTxId = "older-payment")
        coEvery { pendingPayments.blockingPayment(job.txId, job.address, job.token) } returns attempt
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returnsMany listOf(
            Result.success(failed),
            Result.success(failed.copy(paymentTxId = attempt.paymentTxId)),
        )

        assertTrue(drain())
        assertTrue(checkNotNull(stored).submissionStarted)
        coVerify(exactly = 0) { pendingPayments.markAsError(any()) }

        now = checkNotNull(stored).retryAt
        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 1) { pendingPayments.markAsError(42L) }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun definitiveServerErrorEndsTheJobAndNotifiesWithoutPayingAgain() = runTest {
        stored = job.copy(submissionStarted = true)
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(0L, "", 0.0, AmlStatus.ERROR, emptyList(), 0L))

        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 1) { sync.claim(match { it.eventId == "aml-auto:${job.txId}" }) }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun existingManualReportConsumesQueuedWorkWithoutBilling() = runTest {
        coEvery { reports(job.userId, job.address, job.txId, job.token, any(), any(), any()) } returns
            Result.success(AmlReport(1L, "report", 11.0, AmlStatus.SUCCESS, emptyList(), 1L))

        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 1) { pendingPayments.markAsSuccessful(job.txId, job.address, job.token) }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun reenablingAmlDoesNotChargeAnEarlierRecoveredDeposit() = runTest {
        stored = job.copy(fromHistory = true)
        every { preferences.getLong(any(), 0L) } returns (job.createdAt + 1)

        assertFalse(drain())

        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun optedOutOrPrivateModeCannotStartABackgroundCharge() = runTest {
        every { EmergencyPrivacy.active(context) } returns true
        assertFalse(drain())

        every { EmergencyPrivacy.active(context) } returns false
        every { preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true) } returns false
        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 0) { reports(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun returningToSameWalletDuringPreparationInvalidatesTheBackgroundPayment() = runTest {
        coEvery { payments.pay(job.address, job.txId, job.token, null, true, any(), any()) } coAnswers {
            val canSubmit = arg<() -> Boolean>(6)
            assertTrue(canSubmit())

            wallet.value = ActiveWalletManager.Selection(2)
            wallet.value = ActiveWalletManager.Selection(1)

            assertFalse(canSubmit())
            AmlPaymentOutcome.Unavailable
        }

        assertTrue(drain())
        assertFalse(checkNotNull(stored).submissionStarted)
    }

    @Test
    fun queuedWorkFromBeforeProfileMergeDoesNotChargeTheNewProfile() = runTest {
        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 8)

        assertFalse(drain())

        assertNull(stored)
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    private suspend fun drain(): Boolean = AutomaticAmlQueue(
        database, wallets, lock, auth, reports, payments, receipts,
        WalletPrivacy { EmergencyPrivacy.active(context) }, AutoAmlSettingsRepositoryImpl(preferences),
        NotificationDelivery(database),
        WalletQueueNotifications(context, mockk(), mockk()),
    ).drain { now }
}

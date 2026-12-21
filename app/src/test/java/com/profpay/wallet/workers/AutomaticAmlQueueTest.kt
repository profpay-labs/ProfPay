package com.profpay.wallet.workers

import android.content.Context
import android.content.SharedPreferences
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.core.database.dao.wallet.AutomaticAmlJobDao
import com.profpay.core.database.dao.wallet.PendingAmlTransactionDao
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.AutomaticAmlJob
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.R
import com.profpay.wallet.security.EmergencyPrivacy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AutomaticAmlQueueTest {
    private val job = AutomaticAmlJob("transfer", 1, 7, "receiving-cell", "USDT", System.currentTimeMillis())
    private var stored: AutomaticAmlJob? = job
    private val jobs = mockk<AutomaticAmlJobDao>()
    private val pendingPayments = mockk<PendingAmlTransactionDao>(relaxUnitFun = true)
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

    @BeforeEach
    fun setUp() {
        mockkObject(EmergencyPrivacy)
        every { EmergencyPrivacy.active(context) } returns false
        every { context.getString(R.string.preference_file_key) } returns "wallet-settings"
        every { context.getSharedPreferences("wallet-settings", Context.MODE_PRIVATE) } returns preferences
        every { preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true) } returns true
        every { database.getAutomaticAmlJobDao() } returns jobs
        every { database.getProfileDao() } returns profiles
        every { database.getAddressDao() } returns addresses
        every { database.getPendingAmlTransactionDao() } returns pendingPayments

        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 7)
        coEvery { addresses.getAddressEntityByAddress(job.address) } returns
            AddressEntity(2, job.walletId, "Tron", job.address, "public", false, 1, 1)
        coEvery { jobs.jobs(job.walletId, any()) } answers { listOfNotNull(stored) }
        coEvery { jobs.remove(job.txId) } answers { stored = null }
        coEvery { jobs.removeUnsubmitted() } answers {
            if (stored?.submissionStarted == false) stored = null
        }
        coEvery { reports(job.userId, job.address, job.txId, job.token, any()) } returns
            Result.failure(AmlError.ReportNotFound(job.txId))
    }

    @AfterEach
    fun tearDown() = unmockkObject(EmergencyPrivacy)

    @Test
    fun restartBeforeSubmissionProcessesTheStoredJob() = runTest {
        lock.lock()
        assertFalse(queue().drain())

        lock.unlock()
        coEvery { payments.pay(job.address, job.txId, job.token, null, true, any(), any()) } coAnswers {
            assertTrue(arg<() -> Boolean>(6).invoke())
            AmlPaymentOutcome.Accepted
        }

        assertFalse(queue().drain())
        assertNull(stored)
        coVerify(exactly = 1) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun lostPaymentResponseChecksServerAfterRestartWithoutSendingAgain() = runTest {
        coEvery { payments.pay(job.address, job.txId, job.token, null, true, any(), any()) } answers {
            stored = job.copy(submissionStarted = true)
            AmlPaymentOutcome.Pending
        }

        assertTrue(queue().drain())
        assertTrue(queue().drain())

        coEvery { reports(job.userId, job.address, job.txId, job.token, any()) } returns
            Result.success(AmlReport(1L, "", 0.0, AmlStatus.PENDING, emptyList(), 1L))
        assertFalse(queue().drain())
        assertNull(stored)
        coVerify(exactly = 1) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 3) { reports(job.userId, job.address, job.txId, job.token, any()) }
    }

    @Test
    fun existingManualReportConsumesQueuedWorkWithoutBilling() = runTest {
        coEvery { reports(job.userId, job.address, job.txId, job.token, any()) } returns
            Result.success(AmlReport(1L, "report", 11.0, AmlStatus.SUCCESS, emptyList(), 1L))

        assertFalse(queue().drain())

        assertNull(stored)
        coVerify(exactly = 1) { pendingPayments.markAsSuccessful(job.txId) }
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun optedOutOrPrivateModeCannotStartABackgroundCharge() = runTest {
        every { EmergencyPrivacy.active(context) } returns true
        assertFalse(queue().drain())

        every { EmergencyPrivacy.active(context) } returns false
        every { preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true) } returns false
        assertFalse(queue().drain())

        assertNull(stored)
        coVerify(exactly = 0) { reports(any(), any(), any(), any(), any()) }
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

        assertTrue(queue().drain())
        assertFalse(checkNotNull(stored).submissionStarted)
    }

    @Test
    fun queuedWorkFromBeforeProfileMergeDoesNotChargeTheNewProfile() = runTest {
        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 8)

        assertFalse(queue().drain())

        assertNull(stored)
        coVerify(exactly = 0) { payments.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    private fun queue() = AutomaticAmlQueue(context, database, wallets, lock, auth, reports, payments)
}

package com.profpay.wallet.notification

import android.content.Context
import android.content.SharedPreferences
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.workers.AutomaticAmlScheduler
import com.profpay.wallet.workers.BalanceRefreshScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PushEventHandlerTest {
    private val db = mockk<AppDatabase>()
    private val sync = mockk<WalletSyncDao>()
    private val profiles = mockk<WalletProfileDao>()
    private val verifier = mockk<ConfirmedTransferVerifier>()
    private val addressRepository = mockk<AddressLocalRepository>()
    private val centralAddresses = mockk<CentralAddressLocalRepository>()
    private val processor = mockk<IncomingTransactionProcessor>()
    private val context = mockk<Context>()
    private val preferences = mockk<SharedPreferences>()
    private val automaticAml = mockk<AutomaticAmlScheduler>(relaxUnitFun = true)
    private val balanceRefresh = mockk<BalanceRefreshScheduler>(relaxUnitFun = true)

    private val handler = PushEventHandler(
        db,
        verifier,
        centralAddresses,
        mockk<PendingAmlTransactionLocalRepository>(),
        mockk<PendingTransactionLocalRepository>(),
        addressRepository,
        mockk<SmartContractLocalRepository>(),
        processor,
        automaticAml,
        balanceRefresh,
    )

    private val event = PushEvent.NewTransaction(
        txid = "confirmed-tx",
        targetAddress = "receiver",
        from = "sender",
        to = "receiver",
        amount = "5000000",
        token = TransactionToken.USDT,
        type = RestTransactionType.DEFAULT,
        blockTimestamp = 1L,
    )

    @BeforeEach
    fun setUp() {
        every { db.getWalletSyncDao() } returns sync
        coEvery { sync.claim(any()) } returns 1L
        coEvery { verifier.verifiedKey(any()) } returns "log:0"
        mockkObject(EmergencyPrivacy)
        every { EmergencyPrivacy.active(context) } returns false
        every { db.getWalletProfileDao() } returns profiles
        coEvery { profiles.hasAnyWalletProfile() } returns true

        mockkObject(NotificationUtils)
        every { context.getString(any()) } returns "preferences"
        every { context.getSharedPreferences("preferences", Context.MODE_PRIVATE) } returns preferences
        every { preferences.getBoolean(any(), any()) } returns false
        every { NotificationUtils.showNotification(any(), any(), any(), any(), any()) } returns true
        coEvery { addressRepository.getByAddress("receiver") } returns WalletAddressLocal(
            walletId = 1L,
            blockchainName = "Tron",
            address = "receiver",
            publicKey = "",
            isGeneralAddress = true,
            sotIndex = 0,
            sotDerivationIndex = 0,
        )
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(NotificationUtils, EmergencyPrivacy)
    }

    @Test
    fun `shows confirmed push even when transaction is already in history`() = runBlocking {
        coEvery { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.ProcessResult.Skipped

        handler.handle(context, event)

        coVerify(exactly = 1) {
            sync.claim(match {
                it.eventId == "confirmed-tx:log:0" && it.transfer?.let { target ->
                    target.walletId == 1L && target.recipient == "receiver" && target.token == "USDT"
                } == true
            })
        }
        verify(exactly = 1) {
            NotificationUtils.showNotification(
                context,
                "Получено 5 USDT",
                "Отправитель · sender",
                any(),
                "confirmed-tx:log:0",
            )
        }
    }

    @Test
    fun `preserves the event key for a confirmed central deposit`() = runBlocking {
        coEvery { centralAddresses.get() } returns CentralAddressLocal(address = "receiver", publicKey = "", privateKey = "")
        coEvery { verifier.verifiedKey(any()) } returns "trx"
        coEvery {
            processor.processCentralAddressTransaction(any(), any(), any(), any(), any(), any(), "trx", any())
        } returns IncomingTransactionProcessor.CentralAddressResult.Deposited(5_000_000.toBigInteger(), "TRX", "sender")

        val deposit = event.copy(type = RestTransactionType.CENTRAL, token = TransactionToken.TRX, eventKey = "trx")
        handler.handle(context, deposit)

        every { EmergencyPrivacy.active(context) } returns true
        handler.handle(context, deposit.copy(txid = "private-tx"))

        coVerify(exactly = 1) {
            processor.processCentralAddressTransaction("confirmed-tx", any(), any(), any(), any(), any(), "trx", true)
            processor.processCentralAddressTransaction("private-tx", any(), any(), any(), any(), any(), "trx", false)
        }
        coVerify { verifier.verifiedKey(match { it.eventKey == "trx" }) }

        verify(exactly = 1) {
            NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:trx")
        }
    }

    @Test
    fun privateNotificationsDoNotEnablePaidChecksOrNotifyAfterRemoval() = runBlocking {
        every { EmergencyPrivacy.active(context) } returns true
        every { preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true) } returns true
        coEvery {
            processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns IncomingTransactionProcessor.ProcessResult.Skipped

        handler.handle(context, event)
        coVerify(exactly = 1) {
            processor.processNewTransaction("confirmed-tx", any(), any(), any(), any(), any(), any(), false, "log:0")
        }

        val sent = PushEvent.TransferSuccess("sent", "sender", 5000000L, "USDT")
        handler.handle(context, sent)
        coEvery { profiles.hasAnyWalletProfile() } returns false
        handler.handle(context, sent.copy(txid = "removed"))

        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:log:0") }
        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:sent") }
        verify(exactly = 0) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:removed") }
    }

    @Test
    fun forwardsAmlDefaultAndRespectsExplicitOptOut() = runBlocking {
        every { preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true) } returnsMany listOf(true, false)
        coEvery {
            processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns IncomingTransactionProcessor.ProcessResult.Skipped

        handler.handle(context, event)
        handler.handle(context, event.copy(txid = "another-tx"))

        coVerify(exactly = 1) {
            processor.processNewTransaction("confirmed-tx", any(), any(), any(), any(), any(), any(), true, "log:0")
            processor.processNewTransaction("another-tx", any(), any(), any(), any(), any(), any(), false, "log:0")
        }
        verify(exactly = 1) { automaticAml.request() }
        verify(exactly = 2) { balanceRefresh.request() }
    }

    @Test
    fun redeliveryAfterDismissalDoesNotShowTheSameEventAgain() = runBlocking {
        coEvery { sync.claim(any()) } returnsMany listOf(1L, -1L, 2L)
        coEvery { verifier.verifiedKey(any()) } returnsMany listOf("log:0", "log:0", "log:2")
        coEvery { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.ProcessResult.Skipped

        repeat(3) { handler.handle(context, event) }

        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:log:0") }
        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:log:2") }
    }

    @Test
    fun `rejects a push that does not match the confirmed transfer`() = runBlocking {
        coEvery { verifier.verifiedKey(any()) } returns null

        handler.handle(context, event)

        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any()) }
        verify(exactly = 0) { balanceRefresh.request() }
    }

    @Test
    fun `does not show push for an address absent from the wallet`() = runBlocking {
        coEvery { addressRepository.getByAddress("receiver") } returns null

        handler.handle(context, event)

        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any()) }
        verify(exactly = 0) { balanceRefresh.request() }
    }
}

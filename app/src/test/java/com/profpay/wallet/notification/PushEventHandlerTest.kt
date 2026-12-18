package com.profpay.wallet.notification

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.profpay.data.aml.service.AmlPaymentProcessor
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import io.mockk.coEvery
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
    private val verifier = mockk<ConfirmedTransferVerifier>()
    private val addressRepository = mockk<AddressLocalRepository>()
    private val centralAddresses = mockk<CentralAddressLocalRepository>()
    private val processor = mockk<IncomingTransactionProcessor>()
    private val context = mockk<Context>()
    private val intent = mockk<Intent>()
    private val preferences = mockk<SharedPreferences>()

    private val handler = PushEventHandler(
        db,
        verifier,
        centralAddresses,
        mockk<PendingAmlTransactionLocalRepository>(),
        mockk<PendingTransactionLocalRepository>(),
        mockk<TransactionLocalRepository>(),
        addressRepository,
        mockk<SmartContractLocalRepository>(),
        processor,
        mockk<AmlPaymentProcessor>(),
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
        mockkObject(NotificationUtils)
        every { intent.getStringExtra(any()) } returns null
        every { context.getString(any()) } returns "preferences"
        every { context.getSharedPreferences("preferences", Context.MODE_PRIVATE) } returns preferences
        every { preferences.getBoolean(any(), any()) } returns false
        every { NotificationUtils.showNotification(any(), any(), any(), any(), any()) } returns Unit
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
        unmockkObject(NotificationUtils)
    }

    @Test
    fun `shows confirmed push even when transaction is already in history`() = runBlocking {
        coEvery { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.ProcessResult.Skipped

        handler.handle(context, event, intent)

        verify(exactly = 1) {
            NotificationUtils.showNotification(
                context,
                "💰 Получено: 5 USDT",
                any(),
                any(),
                "confirmed-tx:log:0",
            )
        }
    }

    @Test
    fun `preserves the event key for a confirmed central deposit`() = runBlocking {
        coEvery { centralAddresses.get() } returns CentralAddressLocal(address = "receiver", publicKey = "", privateKey = "")
        every { intent.getStringExtra("transferEventKey") } returns "trx"
        coEvery { verifier.verifiedKey(any()) } returns "trx"
        coEvery {
            processor.processCentralAddressTransaction(any(), any(), any(), any(), any(), any(), "trx")
        } returns IncomingTransactionProcessor.CentralAddressResult.Deposited(5_000_000.toBigInteger(), "TRX", "sender")

        handler.handle(context, event.copy(type = RestTransactionType.CENTRAL, token = TransactionToken.TRX), intent)

        verify(exactly = 1) {
            NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:trx")
        }
    }

    @Test
    fun redeliveryAfterDismissalDoesNotShowTheSameEventAgain() = runBlocking {
        coEvery { sync.claim(any()) } returnsMany listOf(1L, -1L, 2L)
        coEvery { verifier.verifiedKey(any()) } returnsMany listOf("log:0", "log:0", "log:2")
        coEvery { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.ProcessResult.Skipped

        repeat(3) { handler.handle(context, event, intent) }

        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:log:0") }
        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "confirmed-tx:log:2") }
    }

    @Test
    fun `rejects a push that does not match the confirmed transfer`() = runBlocking {
        coEvery { verifier.verifiedKey(any()) } returns null
        handler.handle(context, event, intent)
        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `does not show push for an address absent from the wallet`() = runBlocking {
        coEvery { addressRepository.getByAddress("receiver") } returns null

        handler.handle(context, event, intent)

        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any()) }
    }
}
